import React, { lazy, Suspense } from 'react'
import ReactDOM from 'react-dom/client'
import Customer from './Customer.jsx'
import {Center, ChakraProvider, Spinner} from '@chakra-ui/react'
import { createBrowserRouter, RouterProvider } from "react-router-dom";
import Login from "./components/login/Login.jsx";
import ChoreoCallback from "./components/login/ChoreoCallback.jsx";
import {CHOREO_CALLBACK_PATH} from "./services/choreo.js";
import Signup from "./components/signup/Signup";
import AuthProvider from "./components/context/AuthContext.jsx";
import ProtectedRoute from "./components/shared/ProtectedRoute.jsx";
import '@fontsource/figtree/600'
import './index.css'
import theme from './theme.js'

// The dashboard brings the chart library, so it is downloaded only when opened.
const Dashboard = lazy(() => import("./Dashboard.jsx"));

const PageSpinner = () => (
    <Center minH="100vh">
        <Spinner size="xl" color="blue.500" label="Loading page" />
    </Center>
);

const router = createBrowserRouter([
    {
        path: "/",
        element: <Login />
    },
    {
        path: "/signup",
        element: <Signup />
    },
    {
        path: CHOREO_CALLBACK_PATH,
        element: <ChoreoCallback />
    },
    {
        path: "dashboard",
        element: <ProtectedRoute><Suspense fallback={<PageSpinner />}><Dashboard/></Suspense></ProtectedRoute>
    },
    {
        path: "dashboard/customers",
        element: <ProtectedRoute><Customer /></ProtectedRoute>
    }
])

ReactDOM
    .createRoot(document.getElementById('root'))
    .render(
        <React.StrictMode>
            <ChakraProvider theme={theme}>
                <AuthProvider>
                    <RouterProvider router={router} />
                </AuthProvider>
            </ChakraProvider>
        </React.StrictMode>,
    )
